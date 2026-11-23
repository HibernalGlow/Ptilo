package org.ptilo.core.domain.download

import kotlinx.serialization.Serializable

/** 目标路径已存在时后端应采取的动作。 */
@Serializable
enum class OverwritePolicy {
    /** 复用已存在文件，跳过写入。 */
    Skip,

    /** 删除旧文件，写入新文件。 */
    Replace,

    /** 在扩展名前追加 ` (N)`，直到找到未占用的名字。 */
    Rename,
}

/**
 * 用户选择的存储后端种类及各后端所需的附加数据。
 *
 * 移植自上游 `ceui.pixiv.download.config.StorageChoice`。与上游的差异：上游的
 * `Saf` 直接持有 `android.net.Uri`，这里改为跨平台的 `String`（URI 字符串），并新增
 * [Directory] 以支持 Desktop / CLI 的普通目录选择。MediaStore 仍作为 Android 专有
 * 枚举保留，供 Android 端适配层使用。
 */
sealed interface StorageChoice {

    data class MediaStore(val collection: Collection) : StorageChoice {
        enum class Collection { Images, Downloads }
    }

    data class Saf(val treeUri: String) : StorageChoice

    /** Desktop / CLI 的普通文件系统目录。 */
    data class Directory(val path: String) : StorageChoice

    data object AppCache : StorageChoice

    /**
     * 供「下载类」产物（小说 / 简介 / 备份 / 日志）使用时该落在哪：相册卷 Pictures
     * 只收 image 类 MIME，MediaStore 会拒收 text/plain、application/json 的插入，所以
     * Images 一律换成 Downloads；SAF / Directory / AppCache 原样返回。
     */
    fun forDownloadsBucket(): StorageChoice = when (this) {
        is MediaStore ->
            if (collection == MediaStore.Collection.Images) MediaStore(MediaStore.Collection.Downloads) else this
        is Saf, is Directory, AppCache -> this
    }
}

/** 某个桶的用户覆盖项。任一字段为 null 时回退到 [DownloadConfig.defaults] 层。 */
data class BucketConfig(
    val template: String? = null,
    val storage: StorageChoice? = null,
    val overwrite: OverwritePolicy? = null,
)

/** 必填默认层：每个字段都非空，作为 [BucketConfig] 的兜底。 */
data class BucketDefaults(
    val template: String,
    val storage: StorageChoice,
    val overwrite: OverwritePolicy = OverwritePolicy.Replace,
)

/** [DownloadConfig.resolve] 的产物，保证字段完整，下游看不到 null。 */
data class ResolvedBucket(
    val template: String,
    val storage: StorageChoice,
    val overwrite: OverwritePolicy,
)

/**
 * 完整的用户可编辑下载配置。
 *
 * 分层：
 *   [defaults]  —— 每个桶都必须回退到的默认值
 *   [perBucket] —— 可选的按桶覆盖；任一 null 字段继承 defaults
 *
 * 移植自上游 `ceui.pixiv.download.config.DownloadConfig`。`Bucket.TempCache` 不对用户
 * 开放，固定使用 [StorageChoice.AppCache] 与 [DefaultTemplates.TEMP]。
 */
data class DownloadConfig(
    val version: Int = VERSION,
    val defaults: BucketDefaults = defaultDefaults(),
    val perBucket: Map<Bucket, BucketConfig> = emptyMap(),
    val wifiOnly: Boolean = false,

    /** true = 页码从 1 开始（p1, p2, …）；false = 从 0 开始（p0, p1, …）。 */
    val pageIndexFrom1: Boolean = true,

    /** true = 给 `{page}` 补零，让多页在按字符串排序的图库里顺序正确。 */
    val padPageNumber: Boolean = false,
) {

    val pageNumbering: PageNumbering
        get() = PageNumbering(indexFrom1 = pageIndexFrom1, padded = padPageNumber)

    fun resolve(bucket: Bucket): ResolvedBucket {
        require(bucket != Bucket.TempCache) {
            "Bucket.TempCache is not user-configurable; resolve it through the download engine"
        }
        val override = perBucket[bucket]
        // NovelSeries / Caption 是后加的桶：旧配置里没有它们的条目，空缺字段若照常
        // 掉回 defaults，合集/简介会拿到插画模板 + 图片卷（Pictures/）。所以模板缺省用
        // 各自默认值，存储/覆盖策略先跟小说走，再退到 defaults。
        val inherited = when (bucket) {
            Bucket.NovelSeries, Bucket.Caption -> perBucket[Bucket.Novel]
            else -> null
        }
        // Backup 同理：不能掉回插画模板，否则备份会渲染成 ShaftImages/_0.json。
        val fallbackTemplate = when (bucket) {
            Bucket.NovelSeries -> DefaultTemplates.NOVEL_SERIES
            Bucket.Caption -> DefaultTemplates.CAPTION
            Bucket.Backup -> DefaultTemplates.BACKUP
            Bucket.UgoiraZip -> DefaultTemplates.UGOIRA_ZIP
            Bucket.UgoiraGif -> DefaultTemplates.UGOIRA_GIF
            Bucket.UgoiraMp4 -> DefaultTemplates.UGOIRA_MP4
            else -> defaults.template
        }
        // 备份是 JSON 快照，冲突时不能覆盖也不能跳过：强制重命名，避免旧备份被静默替换。
        val overwrite = if (bucket == Bucket.Backup) {
            OverwritePolicy.Rename
        } else {
            override?.overwrite ?: inherited?.overwrite ?: defaults.overwrite
        }
        val storage = override?.storage ?: inherited?.storage ?: defaults.storage
        return ResolvedBucket(
            template = override?.template ?: fallbackTemplate,
            storage = when (bucket) {
                Bucket.Illust, Bucket.Ugoira, Bucket.UgoiraZip, Bucket.UgoiraGif, Bucket.UgoiraMp4 -> storage
                else -> storage.forDownloadsBucket()
            },
            overwrite = overwrite,
        )
    }

    fun withBucket(bucket: Bucket, config: BucketConfig): DownloadConfig =
        copy(perBucket = perBucket + (bucket to config))

    fun withoutOverride(bucket: Bucket): DownloadConfig =
        copy(perBucket = perBucket - bucket)

    companion object {
        const val VERSION = 1

        fun defaultDefaults(): BucketDefaults = BucketDefaults(
            template = DefaultTemplates.ILLUST,
            storage = StorageChoice.Directory(""),
            overwrite = OverwritePolicy.Replace,
        )
    }
}
