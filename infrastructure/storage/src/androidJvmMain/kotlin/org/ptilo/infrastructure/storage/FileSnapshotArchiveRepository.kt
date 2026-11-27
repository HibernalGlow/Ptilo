package org.ptilo.infrastructure.storage

import ceui.pixiv.snapshot.SnapshotArchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.ptilo.core.contracts.SnapshotManifestBundleDto
import org.ptilo.core.domain.SnapshotArchiveManifest
import org.ptilo.core.domain.SnapshotArchiveRepository
import org.ptilo.core.domain.SnapshotOfflineUgoira
import org.ptilo.core.domain.currentTimeMillis
import java.io.File

/**
 * 基于上游 `ceui.pixiv.snapshot.SnapshotArchive` 的跨平台 `.shaftsnap` 离线快照仓库。
 */
class FileSnapshotArchiveRepository(
    private val rootDir: File
) : SnapshotArchiveRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private fun ensureRoot(): File = rootDir.apply { mkdirs() }

    private fun snapshotDir(snapshotId: String): File {
        val safe = snapshotId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(ensureRoot(), safe)
    }

    private fun readManifest(dir: File): SnapshotArchiveManifest? {
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) return null
        return runCatching {
            val bundle = json.decodeFromString<SnapshotManifestBundleDto>(manifestFile.readText())
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            bundle.toManifest(
                archivePath = dir.absolutePath,
                fileCount = files.size,
                totalSize = files.sumOf { it.length() }
            )
        }.getOrNull()
    }

    override suspend fun listSnapshots(includeAuto: Boolean): List<SnapshotArchiveManifest> = withContext(Dispatchers.IO) {
        ensureRoot().listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull(::readManifest)
            ?.filter { includeAuto || !it.isAuto }
            ?.sortedByDescending { it.createdAt }
            .orEmpty()
    }

    override suspend fun getSnapshot(snapshotId: String): SnapshotArchiveManifest? = withContext(Dispatchers.IO) {
        readManifest(snapshotDir(snapshotId))
    }

    override suspend fun findByIllustId(illustId: Long): SnapshotArchiveManifest? = withContext(Dispatchers.IO) {
        listSnapshots(includeAuto = true).firstOrNull { it.illustId == illustId }
    }

    override suspend fun saveSnapshot(bundle: SnapshotManifestBundleDto): SnapshotArchiveManifest = withContext(Dispatchers.IO) {
        val dir = snapshotDir(bundle.snapshotId).apply { mkdirs() }
        val canonicalRoot = dir.canonicalFile
        val normalized = if (bundle.createdAt > 0L) bundle else bundle.copy(createdAt = currentTimeMillis())
        File(dir, MANIFEST_FILE).writeText(json.encodeToString(normalized))
        bundle.illust?.let { File(dir, "illust.json").writeText(json.encodeToString(it)) }
        bundle.comments?.let { File(dir, "comments.json").writeText(json.encodeToString(it)) }
        bundle.assets.forEach { (relativePath, sourcePath) ->
            val src = File(sourcePath)
            if (src.isFile) {
                val target = File(dir, relativePath.trimStart('/', '\\')).canonicalFile
                if (target.path.startsWith(canonicalRoot.path + File.separator)) {
                    target.parentFile?.mkdirs()
                    src.copyTo(target, overwrite = true)
                }
            }
        }
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        normalized.toManifest(dir.absolutePath, files.size, files.sumOf { it.length() })
    }

    override suspend fun promoteAutoSnapshot(snapshotId: String): SnapshotArchiveManifest? = withContext(Dispatchers.IO) {
        val dir = snapshotDir(snapshotId)
        val manifestFile = File(dir, MANIFEST_FILE)
        if (!manifestFile.isFile) return@withContext null
        val bundle = json.decodeFromString<SnapshotManifestBundleDto>(manifestFile.readText())
        val promoted = bundle.copy(isAuto = false)
        manifestFile.writeText(json.encodeToString(promoted))
        readManifest(dir)
    }

    override suspend fun deleteSnapshot(snapshotId: String): Boolean = withContext(Dispatchers.IO) {
        val dir = snapshotDir(snapshotId)
        dir.exists() && dir.deleteRecursively()
    }

    override suspend fun loadOfflineUgoira(snapshotId: String): SnapshotOfflineUgoira? = withContext(Dispatchers.IO) {
        val dir = snapshotDir(snapshotId)
        val manifest = readManifest(dir) ?: return@withContext null
        val framesDir = File(dir, "ugoira_frames")
        if (!framesDir.isDirectory) return@withContext null
        val frameFiles = framesDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".json", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?.map { it.absolutePath }
            .orEmpty()
        if (frameFiles.isEmpty()) return@withContext null
        val delaysFile = File(framesDir, "delays.json")
        val delays = if (delaysFile.isFile) {
            runCatching {
                val root = json.parseToJsonElement(delaysFile.readText())
                val arr: JsonArray = when (root) {
                    is JsonArray -> root
                    else -> root.jsonObject["delays"]?.jsonArray ?: JsonArray(emptyList())
                }
                arr.map { (it as? JsonPrimitive)?.intOrNull ?: 100 }
            }.getOrDefault(List(frameFiles.size) { 100 })
        } else {
            List(frameFiles.size) { 100 }
        }
        val mp4 = File(dir, "ugoira.mp4").takeIf { it.isFile }?.absolutePath
        SnapshotOfflineUgoira(
            illustId = manifest.illustId,
            framesDirPath = framesDir.absolutePath,
            frameFiles = frameFiles,
            delaysMs = delays,
            videoMp4Path = mp4
        )
    }

    override suspend fun exportShaftSnapArchive(snapshotId: String, destArchivePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = snapshotDir(snapshotId)
                val dest = File(destArchivePath)
                dest.parentFile?.mkdirs()
                dest.outputStream().use { out ->
                    SnapshotArchive.zipDirectory(dir, out)
                }
                dest.absolutePath
            }
        }

    override suspend fun importShaftSnapArchive(archivePath: String): Result<SnapshotArchiveManifest> =
        withContext(Dispatchers.IO) {
            runCatching {
                val archive = File(archivePath)
                require(archive.isFile) { "快照归档不存在: $archivePath" }
                val tempDir = File(ensureRoot(), ".import_${currentTimeMillis()}").apply { mkdirs() }
                try {
                    archive.inputStream().use { input ->
                        SnapshotArchive.unzip(input, tempDir)
                    }
                    val manifest = readManifest(tempDir)
                        ?: error("无效的 .shaftsnap 归档：缺少 $MANIFEST_FILE")
                    val targetDir = snapshotDir(manifest.snapshotId)
                    if (targetDir.exists()) targetDir.deleteRecursively()
                    check(tempDir.renameTo(targetDir)) { "无法移动导入的快照目录" }
                    readManifest(targetDir) ?: manifest.copy(archivePath = targetDir.absolutePath)
                } finally {
                    if (tempDir.exists()) tempDir.deleteRecursively()
                }
            }
        }

    override suspend fun totalStorageBytes(): Long = withContext(Dispatchers.IO) {
        ensureRoot().walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun SnapshotManifestBundleDto.toManifest(
        archivePath: String,
        fileCount: Int,
        totalSize: Long
    ) = SnapshotArchiveManifest(
        snapshotId = snapshotId,
        illustId = illustId,
        type = type,
        isAuto = isAuto,
        createdAt = createdAt,
        schemaVersion = schemaVersion,
        includeComments = includeComments,
        includeOriginal = includeOriginal,
        originalPageCount = originalPageCount,
        isBookmarked = isBookmarked,
        isFollowed = isFollowed,
        xRestrict = xRestrict,
        pageCount = pageCount,
        title = title,
        authorName = authorName,
        authorId = authorId,
        coverPath = coverPath,
        coverWidth = coverWidth,
        coverHeight = coverHeight,
        fileCount = fileCount,
        totalSize = totalSize,
        archivePath = archivePath
    )

    companion object {
        const val MANIFEST_FILE = "manifest.json"
    }
}
