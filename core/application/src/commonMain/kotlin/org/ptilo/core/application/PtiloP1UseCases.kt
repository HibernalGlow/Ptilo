package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import org.ptilo.core.contracts.DownloadPolicyDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.OverwritePolicyKind
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.ResolvedDownloadTargetDto
import org.ptilo.core.contracts.SnapshotManifestBundleDto
import org.ptilo.core.contracts.UgoiraClipExportResultDto
import org.ptilo.core.contracts.UgoiraClipSpecDto
import org.ptilo.core.domain.DownloadBucket
import org.ptilo.core.domain.DownloadPolicyEngine
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.NovelExportGateway
import org.ptilo.core.domain.NovelExportOptions
import org.ptilo.core.domain.NovelExportOutput
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.SeriesNovelExportOptions
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.SnapshotArchiveManifest
import org.ptilo.core.domain.SnapshotArchiveRepository
import org.ptilo.core.domain.StorageChoice
import org.ptilo.core.domain.UgoiraClipEngine
import org.ptilo.core.domain.UgoiraClipSource
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.download.ItemMeta
import org.ptilo.core.domain.download.OverwritePolicy

/**
 * P1 用例聚合：统一分桶下载策略、多格式小说导出、动图逐帧裁剪导出与离线 `.shaftsnap` 快照归档管理。
 */
class PtiloP1UseCases(
    private val settingsRepository: SettingsRepository,
    private val downloadPolicyEngine: DownloadPolicyEngine,
    private val novelExportGateway: NovelExportGateway,
    private val ugoiraClipEngine: UgoiraClipEngine,
    private val snapshotRepository: SnapshotArchiveRepository
) {
    fun getDownloadPolicy(bucket: DownloadBucket): PtiloResponse<DownloadPolicyDto> {
        val settings = settingsRepository.load()
        val policy = downloadPolicyEngine.policyFor(settings, bucket)
        val location = when (val choice = policy.storageChoice) {
            StorageChoice.AppCache -> "cache"
            is StorageChoice.LocalDirectory -> choice.path
            is StorageChoice.MediaStore -> choice.collection.name
            is StorageChoice.Saf -> choice.treeUri
        }
        return PtiloResponse.success(
            DownloadPolicyDto(
                bucket = bucket.toKind(),
                template = policy.template,
                directoryTemplate = policy.directoryTemplate,
                storageChoice = policy.storageChoice.toKind(),
                storageLocation = location,
                overwritePolicy = policy.overwriteKind(),
                pageIndexFrom1 = policy.pageNumbering.indexFrom1,
                padPageNumber = policy.pageNumbering.padded,
                writeExifTags = policy.writeExifTags,
                wifiOnly = policy.wifiOnly,
                maxConcurrentDownloads = policy.maxConcurrentDownloads
            ),
            meta = PtiloMeta("download.policy")
        )
    }

    fun resolveDownloadTarget(
        bucket: DownloadBucket,
        meta: ItemMeta,
        extension: String,
        exists: (String) -> Boolean = { false }
    ): PtiloResponse<ResolvedDownloadTargetDto> {
        val settings = settingsRepository.load()
        val resolved = downloadPolicyEngine.resolveTarget(settings, bucket, meta, extension, exists = exists)
        val overwriteKind = when (resolved.overwritePolicy) {
            OverwritePolicy.Skip -> OverwritePolicyKind.SKIP
            OverwritePolicy.Replace -> OverwritePolicyKind.REPLACE
            OverwritePolicy.Rename -> OverwritePolicyKind.RENAME
        }
        return PtiloResponse.success(
            ResolvedDownloadTargetDto(
                bucket = resolved.bucket.toKind(),
                relativePath = resolved.relativePath,
                resolvedTarget = resolved.resolvedTarget,
                storageChoice = resolved.storageChoice.toKind(),
                overwritePolicy = overwriteKind,
                skip = resolved.skip,
                mimeType = resolved.mimeType
            ),
            meta = PtiloMeta("download.resolve_target")
        )
    }

    suspend fun exportNovel(
        novel: PixivNovel,
        content: NovelContent,
        options: NovelExportOptions = NovelExportOptions()
    ): PtiloResponse<NovelExportOutput> {
        val start = currentTimeMillis()
        val settings = settingsRepository.load()
        return novelExportGateway.exportNovel(settings, novel, content, options).fold(
            onSuccess = { PtiloResponse.success(it, meta = PtiloMeta("novel.export", currentTimeMillis() - start)) },
            onFailure = { err ->
                if (err is CancellationException) throw err
                PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "导出小说失败")
            }
        )
    }

    suspend fun exportNovelSeries(
        series: NovelSeriesDetailDto,
        chapters: List<Pair<PixivNovel, NovelContent>>,
        options: SeriesNovelExportOptions = SeriesNovelExportOptions(seriesId = series.id)
    ): PtiloResponse<NovelExportOutput> {
        val start = currentTimeMillis()
        val settings = settingsRepository.load()
        return novelExportGateway.exportSeries(settings, series, chapters, options).fold(
            onSuccess = { PtiloResponse.success(it, meta = PtiloMeta("novel.export_series", currentTimeMillis() - start)) },
            onFailure = { err ->
                if (err is CancellationException) throw err
                PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "导出小说系列合集失败")
            }
        )
    }

    suspend fun exportMergedNovels(
        novels: List<Pair<PixivNovel, NovelContent>>,
        options: org.ptilo.core.domain.MergedNovelExportOptions = org.ptilo.core.domain.MergedNovelExportOptions()
    ): PtiloResponse<NovelExportOutput> {
        val start = currentTimeMillis()
        val settings = settingsRepository.load()
        return novelExportGateway.exportMergedNovels(settings, novels, options).fold(
            onSuccess = { PtiloResponse.success(it, meta = PtiloMeta("novel.export_merged", currentTimeMillis() - start)) },
            onFailure = { err ->
                if (err is CancellationException) throw err
                PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "跨系列合并导出小说失败")
            }
        )
    }

    suspend fun exportUgoiraClip(
        source: UgoiraClipSource,
        spec: UgoiraClipSpecDto
    ): PtiloResponse<UgoiraClipExportResultDto> {
        val start = currentTimeMillis()
        return ugoiraClipEngine.exportClipped(source, spec).fold(
            onSuccess = { PtiloResponse.success(it, meta = PtiloMeta("ugoira.clip_export", currentTimeMillis() - start)) },
            onFailure = { err ->
                if (err is CancellationException) throw err
                PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "裁剪导出动图失败")
            }
        )
    }

    suspend fun listSnapshots(includeAuto: Boolean = true): PtiloResponse<List<SnapshotArchiveManifest>> = runCatching {
        PtiloResponse.success(snapshotRepository.listSnapshots(includeAuto), meta = PtiloMeta("snapshot.list"))
    }.getOrElse { err ->
        if (err is CancellationException) throw err
        PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "读取离线快照列表失败")
    }

    suspend fun saveSnapshot(bundle: SnapshotManifestBundleDto): PtiloResponse<SnapshotArchiveManifest> = runCatching {
        PtiloResponse.success(snapshotRepository.saveSnapshot(bundle), meta = PtiloMeta("snapshot.save"))
    }.getOrElse { err ->
        if (err is CancellationException) throw err
        PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "保存离线快照失败")
    }

    suspend fun promoteAutoSnapshot(snapshotId: String): PtiloResponse<SnapshotArchiveManifest> = runCatching {
        val promoted = snapshotRepository.promoteAutoSnapshot(snapshotId)
            ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到快照: $snapshotId")
        PtiloResponse.success(promoted, meta = PtiloMeta("snapshot.promote"))
    }.getOrElse { err ->
        if (err is CancellationException) throw err
        PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "提升自动快照失败")
    }

    suspend fun deleteSnapshot(snapshotId: String): PtiloResponse<Boolean> = runCatching {
        PtiloResponse.success(snapshotRepository.deleteSnapshot(snapshotId), meta = PtiloMeta("snapshot.delete"))
    }.getOrElse { err ->
        if (err is CancellationException) throw err
        PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "删除离线快照失败")
    }

    suspend fun exportSnapshotArchive(snapshotId: String, destArchivePath: String): PtiloResponse<String> =
        snapshotRepository.exportShaftSnapArchive(snapshotId, destArchivePath).fold(
            onSuccess = { PtiloResponse.success(it, meta = PtiloMeta("snapshot.export")) },
            onFailure = { err ->
                if (err is CancellationException) throw err
                PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "导出 .shaftsnap 归档失败")
            }
        )

    suspend fun importSnapshotArchive(archivePath: String): PtiloResponse<SnapshotArchiveManifest> =
        snapshotRepository.importShaftSnapArchive(archivePath).fold(
            onSuccess = { PtiloResponse.success(it, meta = PtiloMeta("snapshot.import")) },
            onFailure = { err ->
                if (err is CancellationException) throw err
                PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "导入 .shaftsnap 归档失败")
            }
        )
}
