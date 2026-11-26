package org.ptilo.core.domain

import org.ptilo.core.contracts.SnapshotManifestBundleDto
import org.ptilo.core.contracts.SnapshotOriginalCoverageDto

/**
 * 离线快照清单领域模型（对齐 Shaft `.shaftsnap` 语义）。
 */
data class SnapshotArchiveManifest(
    val snapshotId: String,
    val illustId: Long,
    val type: String = "illust",
    val isAuto: Boolean = false,
    val createdAt: Long = currentTimeMillis(),
    val schemaVersion: Int = 1,
    val includeComments: Boolean = false,
    val includeOriginal: Boolean = false,
    val originalPageCount: Int? = null,
    val isBookmarked: Boolean = false,
    val isFollowed: Boolean = false,
    val xRestrict: Int? = null,
    val pageCount: Int? = null,
    val title: String? = null,
    val authorName: String? = null,
    val authorId: Long? = null,
    val coverPath: String? = null,
    val coverWidth: Int? = null,
    val coverHeight: Int? = null,
    val fileCount: Int = 0,
    val totalSize: Long = 0L,
    val archivePath: String = ""
) {
    val originalCoverage: SnapshotOriginalCoverageDto
        get() {
            val pages = pageCount
            val orig = originalPageCount
            if (orig == null || pages == null || pages <= 0) {
                return if (includeOriginal) SnapshotOriginalCoverageDto.ALL else SnapshotOriginalCoverageDto.NONE
            }
            return when {
                orig >= pages -> SnapshotOriginalCoverageDto.ALL
                orig > 0 -> SnapshotOriginalCoverageDto.SOME
                else -> SnapshotOriginalCoverageDto.NONE
            }
        }
}

/**
 * 离线快照内保存的动图帧目录与延迟描述。
 */
data class SnapshotOfflineUgoira(
    val illustId: Long,
    val framesDirPath: String,
    val frameFiles: List<String>,
    val delaysMs: List<Int>,
    val videoMp4Path: String? = null
)

/**
 * 离线快照（`.shaftsnap`）仓储契约。
 */
interface SnapshotArchiveRepository {
    suspend fun listSnapshots(includeAuto: Boolean = true): List<SnapshotArchiveManifest>
    suspend fun getSnapshot(snapshotId: String): SnapshotArchiveManifest?
    suspend fun findByIllustId(illustId: Long): SnapshotArchiveManifest?
    suspend fun saveSnapshot(bundle: SnapshotManifestBundleDto): SnapshotArchiveManifest
    suspend fun promoteAutoSnapshot(snapshotId: String): SnapshotArchiveManifest?
    suspend fun deleteSnapshot(snapshotId: String): Boolean
    suspend fun loadOfflineUgoira(snapshotId: String): SnapshotOfflineUgoira?
    suspend fun exportShaftSnapArchive(snapshotId: String, destArchivePath: String): Result<String>
    suspend fun importShaftSnapArchive(archivePath: String): Result<SnapshotArchiveManifest>
    suspend fun totalStorageBytes(): Long
}
