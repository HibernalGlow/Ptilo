package org.ptilo.core.application

import org.ptilo.core.domain.DownloadBucket
import org.ptilo.core.domain.DownloadPolicy
import org.ptilo.core.domain.DownloadPolicyEngine
import org.ptilo.core.domain.ExifMetadataWriter
import org.ptilo.core.domain.PageNumberingPolicy
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ResolvedDownloadTarget
import org.ptilo.core.domain.StorageChoice
import org.ptilo.core.domain.download.DownloadPathContext
import org.ptilo.core.domain.download.DownloadPathPlanner
import org.ptilo.core.domain.download.Flag
import org.ptilo.core.domain.download.ItemMeta
import org.ptilo.core.domain.download.PageNumbering
import org.ptilo.core.domain.download.planIllustDownloadPath

/**
 * 统一分桶下载策略引擎（P1）：
 * 直接复用 `:core:domain` 已同步自 `upstream/pixiv-shaft` 的命名模板、页码规则、路径清洗与冲突处理引擎。
 */
class ShaftDownloadPolicyEngine(
    private val fileSystem: PlatformFileSystem
) : DownloadPolicyEngine {

    override fun policyFor(settings: PtiloSettings, bucket: DownloadBucket): DownloadPolicy {
        val baseDir = DownloadPathPlanner.resolveRoot(settings, null, fileSystem)
        val bucketSubdir = when (bucket) {
            DownloadBucket.ILLUST -> ""
            DownloadBucket.UGOIRA -> "ugoira"
            DownloadBucket.NOVEL -> "novels"
            DownloadBucket.SERIES -> "series"
            DownloadBucket.CAPTION -> "captions"
            DownloadBucket.BACKUP -> "backups"
            DownloadBucket.LOG -> "logs"
        }
        val storagePath = if (bucketSubdir.isBlank()) baseDir else "${baseDir.trimEnd('/')}/$bucketSubdir"
        val fileTemplate = when (bucket) {
            DownloadBucket.ILLUST -> settings.fileNameTemplate.ifBlank { "{id}_{title}_p{page}" }
            DownloadBucket.UGOIRA -> "{id}_{title}_ugoira"
            DownloadBucket.NOVEL -> "{author}_{title}_{id}"
            DownloadBucket.SERIES -> "{author}_{title}_series_{id}"
            DownloadBucket.CAPTION -> "{id}_{title}_caption"
            DownloadBucket.BACKUP -> "ptilo_backup_{id}"
            DownloadBucket.LOG -> "ptilo_log_{id}"
        }
        val dirTemplate = if (bucket == DownloadBucket.ILLUST) {
            DownloadPathPlanner.effectiveDirectoryTemplate(settings.download)
        } else {
            ""
        }
        return DownloadPolicy(
            bucket = bucket,
            template = fileTemplate,
            directoryTemplate = dirTemplate,
            storageChoice = StorageChoice.LocalDirectory(storagePath),
            overwritePolicy = settings.downloadOverwritePolicy,
            pageNumbering = PageNumberingPolicy(
                indexFrom1 = settings.downloadPageIndexFrom1,
                padded = settings.downloadPadPageNumber
            ),
            writeExifTags = false,
            wifiOnly = false,
            maxConcurrentDownloads = settings.maxConcurrentDownloads.coerceIn(1, 16)
        )
    }

    override fun resolveTarget(
        settings: PtiloSettings,
        bucket: DownloadBucket,
        meta: ItemMeta,
        extension: String,
        mimeType: String,
        exists: (String) -> Boolean
    ): ResolvedDownloadTarget {
        val policy = policyFor(settings, bucket)
        val fullTemplate = if (policy.directoryTemplate.isBlank()) {
            policy.template
        } else {
            "${policy.directoryTemplate.trimEnd('/')}/${policy.template.trimStart('/')}"
        }
        val storageRoot = (policy.storageChoice as? StorageChoice.LocalDirectory)?.path
            ?: fileSystem.defaultDownloadsDir()
        val planned = planIllustDownloadPath(
            template = fullTemplate,
            meta = meta,
            extension = extension.trimStart('.').ifBlank { "bin" },
            numbering = PageNumbering(policy.pageNumbering.indexFrom1, policy.pageNumbering.padded),
            overwrite = policy.overwritePolicy,
            exists = { candidateRel ->
                exists("${storageRoot.trimEnd('/')}/${candidateRel.trimStart('/')}")
            }
        )
        val resolvedAbsolute = "${storageRoot.trimEnd('/')}/${planned.relativePath.trimStart('/')}"
        val shouldSkip = policy.overwritePolicy == org.ptilo.core.domain.download.OverwritePolicy.Skip &&
            exists(resolvedAbsolute)
        return ResolvedDownloadTarget(
            bucket = bucket,
            relativePath = planned.relativePath,
            resolvedTarget = resolvedAbsolute,
            storageChoice = policy.storageChoice,
            overwritePolicy = policy.overwritePolicy,
            skip = shouldSkip,
            mimeType = mimeType.ifBlank { inferMimeType(extension) }
        )
    }

    private fun inferMimeType(extension: String): String = when (extension.trimStart('.').lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "zip", "shaftsnap" -> "application/zip"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "html" -> "text/html"
        "epub" -> "application/epub+zip"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }
}

/**
 * 默认安全无副作用 EXIF 写入器（无第三方 native 依赖时保持安全回退）。
 */
class NoOpExifMetadataWriter : ExifMetadataWriter {
    override suspend fun writeMetadata(
        path: String,
        workId: Long,
        title: String,
        authorName: String,
        tags: List<String>
    ): Boolean = false
}
