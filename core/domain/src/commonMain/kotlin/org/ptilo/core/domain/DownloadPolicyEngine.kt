package org.ptilo.core.domain

import org.ptilo.core.contracts.DownloadBucketKind
import org.ptilo.core.contracts.OverwritePolicyKind
import org.ptilo.core.contracts.StorageChoiceKind
import org.ptilo.core.domain.download.ItemMeta
import org.ptilo.core.domain.download.OverwritePolicy

enum class DownloadBucket {
    ILLUST,
    UGOIRA,
    NOVEL,
    SERIES,
    CAPTION,
    BACKUP,
    LOG;

    fun toKind(): DownloadBucketKind = DownloadBucketKind.valueOf(name)
}

sealed interface StorageChoice {
    data object AppCache : StorageChoice
    data class LocalDirectory(val path: String) : StorageChoice
    data class MediaStore(val collection: Collection) : StorageChoice {
        enum class Collection { IMAGES, DOWNLOADS }
    }
    data class Saf(val treeUri: String) : StorageChoice

    fun toKind(): StorageChoiceKind = when (this) {
        AppCache -> StorageChoiceKind.APP_CACHE
        is LocalDirectory -> StorageChoiceKind.LOCAL_DIRECTORY
        is MediaStore -> StorageChoiceKind.MEDIA_STORE
        is Saf -> StorageChoiceKind.SAF
    }
}

data class PageNumberingPolicy(
    val indexFrom1: Boolean = true,
    val padded: Boolean = false
)

data class DownloadPolicy(
    val bucket: DownloadBucket,
    val template: String,
    val directoryTemplate: String = "",
    val storageChoice: StorageChoice = StorageChoice.AppCache,
    val overwritePolicy: OverwritePolicy = OverwritePolicy.Replace,
    val pageNumbering: PageNumberingPolicy = PageNumberingPolicy(),
    val writeExifTags: Boolean = false,
    val wifiOnly: Boolean = false,
    val maxConcurrentDownloads: Int = 3
) {
    fun overwriteKind(): OverwritePolicyKind = when (overwritePolicy) {
        OverwritePolicy.Skip -> OverwritePolicyKind.SKIP
        OverwritePolicy.Replace -> OverwritePolicyKind.REPLACE
        OverwritePolicy.Rename -> OverwritePolicyKind.RENAME
    }
}

data class ResolvedDownloadTarget(
    val bucket: DownloadBucket,
    val relativePath: String,
    val resolvedTarget: String,
    val storageChoice: StorageChoice,
    val overwritePolicy: OverwritePolicy,
    val skip: Boolean = false,
    val mimeType: String = ""
)

/**
 * 统一分桶下载策略与目标路径解析引擎。
 */
interface DownloadPolicyEngine {
    fun policyFor(settings: PtiloSettings, bucket: DownloadBucket): DownloadPolicy

    fun resolveTarget(
        settings: PtiloSettings,
        bucket: DownloadBucket,
        meta: ItemMeta,
        extension: String,
        mimeType: String = "",
        exists: (String) -> Boolean = { false }
    ): ResolvedDownloadTarget
}

/**
 * 跨平台 EXIF / XMP 元数据写入接口。
 */
interface ExifMetadataWriter {
    suspend fun writeMetadata(
        path: String,
        workId: Long,
        title: String,
        authorName: String,
        tags: List<String>
    ): Boolean
}
